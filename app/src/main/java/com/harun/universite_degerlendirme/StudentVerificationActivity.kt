package com.harun.universite_degerlendirme

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Base64
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class StudentVerificationActivity : AppCompatActivity() {
    private var transcriptUri: Uri? = null
    private var transcriptMimeType = ""

    private val transcriptPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) selectTranscript(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_student_verification)
        findViewById<android.view.View>(R.id.rootStudentVerification).applySystemBarPadding()

        findViewById<TextView>(R.id.tvBackFromVerification).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<MaterialButton>(R.id.btnSelectVerificationTranscript).setOnClickListener {
            transcriptPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
        }
        findViewById<MaterialButton>(R.id.btnSubmitStudentVerification).setOnClickListener {
            submitVerification()
        }
    }

    private fun submitVerification() {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null || user.email.isNullOrBlank()) {
            Toast.makeText(this, R.string.login_required_for_request, Toast.LENGTH_LONG).show()
            return
        }
        val barcode = findViewById<TextInputEditText>(R.id.etVerificationBarcode)
            .text?.toString()?.trim().orEmpty()
        val uri = transcriptUri
        findViewById<TextInputLayout>(R.id.tilVerificationBarcode).error =
            if (barcode.isBlank()) getString(R.string.verification_barcode_required_short) else null
        if (barcode.isBlank() || uri == null) {
            if (uri == null) {
                Toast.makeText(this, R.string.verification_transcript_required_short, Toast.LENGTH_LONG).show()
            }
            return
        }
        if (!findViewById<CheckBox>(R.id.cbVerificationTranscriptRedacted).isChecked) {
            Toast.makeText(this, R.string.registration_transcript_redaction_required, Toast.LENGTH_LONG).show()
            return
        }
        val bytes = readDocumentWithinLimit(uri)
        if (bytes == null || !hasValidSignature(bytes, transcriptMimeType)) {
            Toast.makeText(this, R.string.invalid_transcript, Toast.LENGTH_LONG).show()
            return
        }

        val button = findViewById<MaterialButton>(R.id.btnSubmitStudentVerification)
        button.isEnabled = false
        button.setText(R.string.verification_saving)
        val verificationId = ReviewKeys.emailHash(user.email.orEmpty())
        val verification = hashMapOf(
            "authorUid" to user.uid,
            "studentBarcodeHash" to sha256(barcode),
            "transcriptBase64" to Base64.encodeToString(bytes, Base64.NO_WRAP),
            "transcriptContentType" to transcriptMimeType,
            "transcriptSizeBytes" to bytes.size,
            "privacyConfirmed" to true,
            "status" to "pending",
            "createdAt" to FieldValue.serverTimestamp()
        )
        FirebaseFirestore.getInstance().collection("studentVerificationDocuments")
            .document(verificationId)
            .set(verification)
            .addOnSuccessListener {
                Toast.makeText(this, R.string.verification_saved, Toast.LENGTH_LONG).show()
                finish()
            }
            .addOnFailureListener {
                button.isEnabled = true
                button.setText(R.string.submit_student_verification)
                Toast.makeText(this, R.string.verification_save_failed, Toast.LENGTH_LONG).show()
            }
    }

    private fun selectTranscript(uri: Uri) {
        val mimeType = contentResolver.getType(uri).orEmpty()
        if (mimeType !in ALLOWED_TYPES) {
            Toast.makeText(this, R.string.invalid_transcript_type, Toast.LENGTH_LONG).show()
            return
        }
        val details = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            val name = if (nameIndex >= 0) cursor.getString(nameIndex) else "transkript"
            val size = if (sizeIndex >= 0) cursor.getLong(sizeIndex) else 0L
            name to size
        }
        if (details != null && details.second > MAX_SIZE) {
            Toast.makeText(this, R.string.transcript_too_large, Toast.LENGTH_LONG).show()
            return
        }
        transcriptUri = uri
        transcriptMimeType = mimeType
        findViewById<TextView>(R.id.tvSelectedVerificationTranscript).text =
            details?.first ?: getString(R.string.transcript_selected)
    }

    private fun readDocumentWithinLimit(uri: Uri): ByteArray? = runCatching {
        contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_SIZE) return null
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }.getOrNull()

    private fun hasValidSignature(bytes: ByteArray, contentType: String): Boolean {
        val pdf = bytes.size >= 5 && bytes.copyOfRange(0, 5).toString(Charsets.US_ASCII) == "%PDF-"
        val jpeg = bytes.size >= 3 && bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val png = bytes.size >= pngHeader.size &&
            bytes.copyOfRange(0, pngHeader.size).contentEquals(pngHeader)
        return when (contentType) {
            "application/pdf" -> pdf
            "image/jpeg" -> jpeg
            "image/png" -> png
            else -> false
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    companion object {
        private const val MAX_SIZE = 250L * 1024L
        private val ALLOWED_TYPES = setOf("application/pdf", "image/jpeg", "image/png")
    }
}
