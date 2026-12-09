package com.harun.universite_degerlendirme

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Base64
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

class StudentVerificationActivity : AppCompatActivity() {
    private var transcriptUri: Uri? = null
    private var transcriptMimeType = ""
    private var studentDocumentCameraUri: Uri? = null
    private var studentDocumentUri: Uri? = null

    private val transcriptPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) selectTranscript(uri) }

    private val studentDocumentPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) showManualBarcodeEntry() else scanStudentDocument(uri)
    }

    private val studentDocumentCamera = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { captured ->
        val uri = studentDocumentCameraUri
        if (captured && uri != null) {
            scanStudentDocument(uri)
        } else {
            showManualBarcodeEntry(R.string.student_document_camera_failed)
        }
    }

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
        findViewById<MaterialButton>(R.id.btnCaptureVerificationStudentDocument).setOnClickListener {
            captureStudentDocument()
        }
        findViewById<MaterialButton>(R.id.btnSelectVerificationStudentDocument).setOnClickListener {
            studentDocumentPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
        }
        findViewById<MaterialButton>(R.id.btnManualVerificationBarcode).setOnClickListener {
            showManualBarcodeEntry()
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
        val evidenceUri = studentDocumentUri
        findViewById<TextInputLayout>(R.id.tilVerificationBarcode).error =
            if (barcode.isBlank()) getString(R.string.verification_barcode_required_short) else null
        if (barcode.isBlank() || uri == null || evidenceUri == null) {
            if (barcode.isBlank()) showManualBarcodeEntry()
            if (uri == null) {
                Toast.makeText(this, R.string.verification_transcript_required_short, Toast.LENGTH_LONG).show()
            }
            if (evidenceUri == null) {
                Toast.makeText(this, R.string.student_document_required, Toast.LENGTH_LONG).show()
            }
            return
        }
        if (!SecurityValidators.isValidBarcode(barcode)) {
            findViewById<TextInputLayout>(R.id.tilVerificationBarcode).error =
                getString(R.string.verification_barcode_invalid)
            return
        }
        if (!findViewById<CheckBox>(R.id.cbVerificationTranscriptRedacted).isChecked) {
            Toast.makeText(this, R.string.registration_transcript_redaction_required, Toast.LENGTH_LONG).show()
            return
        }
        val bytes = readDocumentWithinLimit(uri)
        if (bytes == null || !DocumentSecurity.hasValidSignature(bytes, transcriptMimeType)) {
            Toast.makeText(this, R.string.invalid_transcript, Toast.LENGTH_LONG).show()
            return
        }
        val studentDocument = StudentDocumentEvidence.prepare(this, evidenceUri)
        if (studentDocument == null) {
            Toast.makeText(this, R.string.student_document_invalid, Toast.LENGTH_LONG).show()
            return
        }

        val button = findViewById<MaterialButton>(R.id.btnSubmitStudentVerification)
        button.isEnabled = false
        button.setText(R.string.verification_saving)
        val verificationId = ReviewKeys.emailHash(user.email.orEmpty())
        val verification = hashMapOf(
            "authorUid" to user.uid,
            "studentBarcodeHash" to sha256(barcode),
            "studentDocumentBase64" to Base64.encodeToString(studentDocument.bytes, Base64.NO_WRAP),
            "studentDocumentContentType" to studentDocument.contentType,
            "studentDocumentSizeBytes" to studentDocument.bytes.size,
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
        if (mimeType !in DocumentSecurity.allowedMimeTypes) {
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
        if (details != null && details.second > DocumentSecurity.MAX_TRANSCRIPT_BYTES) {
            Toast.makeText(this, R.string.transcript_too_large, Toast.LENGTH_LONG).show()
            return
        }
        val displayName = details?.first ?: uri.lastPathSegment.orEmpty()
        if (!DocumentSecurity.fileNameMatchesMime(displayName, mimeType)) {
            Toast.makeText(this, R.string.invalid_transcript_extension, Toast.LENGTH_LONG).show()
            return
        }
        transcriptUri = uri
        transcriptMimeType = mimeType
        findViewById<TextView>(R.id.tvSelectedVerificationTranscript).text =
            details?.first ?: getString(R.string.transcript_selected)
    }

    private fun captureStudentDocument() {
        val directory = File(cacheDir, "student_documents").apply { mkdirs() }
        val file = File(directory, "student-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file,
        )
        studentDocumentCameraUri = uri
        studentDocumentCamera.launch(uri)
    }

    private fun scanStudentDocument(uri: Uri) {
        studentDocumentUri = uri
        setStudentDocumentButtonsEnabled(false)
        Toast.makeText(this, R.string.student_document_scanning, Toast.LENGTH_SHORT).show()
        StudentDocumentBarcodeReader.scan(
            context = this,
            uri = uri,
            onSuccess = { barcode ->
                setStudentDocumentButtonsEnabled(true)
                val barcodeLayout = findViewById<TextInputLayout>(R.id.tilVerificationBarcode)
                barcodeLayout.visibility = View.VISIBLE
                barcodeLayout.error = null
                findViewById<TextInputEditText>(R.id.etVerificationBarcode).setText(barcode)
                findViewById<MaterialButton>(R.id.btnManualVerificationBarcode).visibility = View.GONE
                Toast.makeText(this, R.string.student_document_scan_success, Toast.LENGTH_SHORT).show()
            },
            onFailure = {
                setStudentDocumentButtonsEnabled(true)
                showManualBarcodeEntry(R.string.student_document_scan_failed)
            },
        )
    }

    private fun showManualBarcodeEntry(messageId: Int? = null) {
        findViewById<TextInputLayout>(R.id.tilVerificationBarcode).visibility = View.VISIBLE
        findViewById<MaterialButton>(R.id.btnManualVerificationBarcode).visibility = View.VISIBLE
        if (messageId != null) Toast.makeText(this, messageId, Toast.LENGTH_LONG).show()
    }

    private fun setStudentDocumentButtonsEnabled(enabled: Boolean) {
        findViewById<MaterialButton>(R.id.btnCaptureVerificationStudentDocument).isEnabled = enabled
        findViewById<MaterialButton>(R.id.btnSelectVerificationStudentDocument).isEnabled = enabled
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
                if (total > DocumentSecurity.MAX_TRANSCRIPT_BYTES) return null
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }.getOrNull()

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

}
