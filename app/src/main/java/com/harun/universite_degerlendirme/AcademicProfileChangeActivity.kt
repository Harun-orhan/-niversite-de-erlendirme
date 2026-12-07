package com.harun.universite_degerlendirme

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Base64
import android.view.View
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

class AcademicProfileChangeActivity : AppCompatActivity() {
    private var transcriptUri: Uri? = null
    private var transcriptMimeType = ""
    private var cameraUri: Uri? = null
    private var studentDocumentUri: Uri? = null
    private lateinit var universityCatalog: UniversityCatalog
    private lateinit var departmentService: YokAtlasCatalogService
    private var selectedUniversity: UniversityCatalog.Entry? = null
    private var selectedDepartment: String? = null
    private var currentUniversity = ""
    private var currentDepartment = ""

    private val transcriptPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) selectTranscript(uri)
    }
    private val studentDocumentPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) showManualBarcode() else scanStudentDocument(uri)
    }
    private val studentDocumentCamera = registerForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val uri = cameraUri
        if (captured && uri != null) scanStudentDocument(uri)
        else showManualBarcode(R.string.student_document_camera_failed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_academic_profile_change)
        findViewById<View>(R.id.rootAcademicChange).applySystemBarPadding()
        universityCatalog = UniversityCatalog(this)
        departmentService = YokAtlasCatalogService(this)
        setupAcademicSelectors()
        loadCurrentAcademicProfile()

        findViewById<TextView>(R.id.tvBackFromAcademicChange).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<MaterialButton>(R.id.btnAcademicDocumentCamera).setOnClickListener {
            captureStudentDocument()
        }
        findViewById<MaterialButton>(R.id.btnAcademicDocumentFile).setOnClickListener {
            studentDocumentPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
        }
        findViewById<MaterialButton>(R.id.btnAcademicBarcodeManual).setOnClickListener {
            showManualBarcode()
        }
        findViewById<MaterialButton>(R.id.btnAcademicTranscript).setOnClickListener {
            transcriptPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
        }
        findViewById<MaterialButton>(R.id.btnSubmitAcademicChange).setOnClickListener {
            submitRequest()
        }
    }

    private fun loadCurrentAcademicProfile() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        FirebaseFirestore.getInstance().collection("users").document(user.uid).get()
            .addOnSuccessListener { document ->
                currentUniversity = document.getString("university").orEmpty()
                currentDepartment = document.getString("department").orEmpty()
                findViewById<TextView>(R.id.tvCurrentAcademicProfile).text = getString(
                    R.string.profile_academic_current_value,
                    currentUniversity,
                    currentDepartment,
                )
            }
    }

    private fun setupAcademicSelectors() {
        val universityInput = findViewById<MaterialAutoCompleteTextView>(R.id.etAcademicUniversity)
        val departmentInput = findViewById<MaterialAutoCompleteTextView>(R.id.etAcademicDepartment)
        val universities = universityCatalog.all()
        universityInput.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, universities.map { it.name })
        )
        universityInput.setOnClickListener { universityInput.showDropDown() }
        universityInput.setOnItemClickListener { _, _, position, _ ->
            val entry = universityCatalog.exactEntry(universityInput.adapter.getItem(position).toString())
                ?: return@setOnItemClickListener
            selectedUniversity = entry
            selectedDepartment = null
            universityInput.setText(entry.name, false)
            departmentInput.setText("", false)
            departmentInput.isEnabled = false
            departmentService.loadDepartments(
                entry.yokId,
                onSuccess = { departments ->
                    val names = departments.map { it.name }.distinct().sorted()
                    departmentInput.setAdapter(
                        ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, names)
                    )
                    departmentInput.isEnabled = names.isNotEmpty()
                    if (names.isNotEmpty()) departmentInput.showDropDown()
                },
                onError = {
                    departmentInput.isEnabled = false
                    Toast.makeText(this, R.string.registration_departments_failed, Toast.LENGTH_LONG).show()
                },
            )
        }
        departmentInput.setOnClickListener { departmentInput.showDropDown() }
        departmentInput.setOnItemClickListener { _, _, position, _ ->
            selectedDepartment = departmentInput.adapter.getItem(position).toString()
            departmentInput.setText(selectedDepartment, false)
        }
    }

    private fun submitRequest() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val university = selectedUniversity?.name.orEmpty()
        val department = selectedDepartment.orEmpty()
        val barcode = findViewById<TextInputEditText>(R.id.etAcademicBarcode)
            .text?.toString()?.trim().orEmpty()
        val uri = transcriptUri
        var valid = true
        findViewById<TextInputLayout>(R.id.tilAcademicUniversity).error =
            if (university.isBlank()) getString(R.string.registration_invalid_university) else null
        findViewById<TextInputLayout>(R.id.tilAcademicDepartment).error =
            if (department.isBlank()) getString(R.string.registration_invalid_department) else null
        findViewById<TextInputLayout>(R.id.tilAcademicBarcode).error =
            if (SecurityValidators.isValidBarcode(barcode)) null
            else getString(R.string.verification_barcode_invalid)
        if (university.isBlank() || department.isBlank() || !SecurityValidators.isValidBarcode(barcode)) {
            valid = false
        }
        if (university == currentUniversity && department == currentDepartment) {
            Toast.makeText(this, R.string.profile_academic_same, Toast.LENGTH_LONG).show()
            valid = false
        }
        if (uri == null) {
            Toast.makeText(this, R.string.verification_transcript_required_short, Toast.LENGTH_LONG).show()
            valid = false
        }
        if (studentDocumentUri == null) {
            Toast.makeText(this, R.string.student_document_required, Toast.LENGTH_LONG).show()
            valid = false
        }
        if (!findViewById<CheckBox>(R.id.cbAcademicPrivacy).isChecked) {
            Toast.makeText(this, R.string.registration_transcript_redaction_required, Toast.LENGTH_LONG).show()
            valid = false
        }
        if (!valid || uri == null) return

        val transcriptBytes = readDocumentWithinLimit(uri)
        if (transcriptBytes == null || !DocumentSecurity.hasValidSignature(transcriptBytes, transcriptMimeType)) {
            Toast.makeText(this, R.string.invalid_transcript, Toast.LENGTH_LONG).show()
            return
        }
        val studentDocument = StudentDocumentEvidence.prepare(this, studentDocumentUri!!)
        if (studentDocument == null) {
            Toast.makeText(this, R.string.student_document_invalid, Toast.LENGTH_LONG).show()
            return
        }

        val button = findViewById<MaterialButton>(R.id.btnSubmitAcademicChange)
        button.isEnabled = false
        val request = hashMapOf(
            "authorUid" to user.uid,
            "currentUniversity" to currentUniversity,
            "currentDepartment" to currentDepartment,
            "requestedUniversity" to university,
            "requestedDepartment" to department,
            "studentBarcodeHash" to sha256(barcode.uppercase()),
            "studentDocumentBase64" to Base64.encodeToString(studentDocument.bytes, Base64.NO_WRAP),
            "studentDocumentContentType" to studentDocument.contentType,
            "studentDocumentSizeBytes" to studentDocument.bytes.size,
            "transcriptBase64" to Base64.encodeToString(transcriptBytes, Base64.NO_WRAP),
            "transcriptContentType" to transcriptMimeType,
            "transcriptSizeBytes" to transcriptBytes.size,
            "privacyConfirmed" to true,
            "status" to "pending",
            "createdAt" to FieldValue.serverTimestamp(),
        )
        FirebaseFirestore.getInstance().collection("academicProfileChangeRequests")
            .document(user.uid)
            .set(request)
            .addOnSuccessListener {
                Toast.makeText(this, R.string.profile_academic_request_sent, Toast.LENGTH_LONG).show()
                finish()
            }
            .addOnFailureListener {
                button.isEnabled = true
                Toast.makeText(this, R.string.profile_academic_request_failed, Toast.LENGTH_LONG).show()
            }
    }

    private fun captureStudentDocument() {
        val directory = File(cacheDir, "student_documents").apply { mkdirs() }
        val file = File(directory, "academic-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        cameraUri = uri
        studentDocumentCamera.launch(uri)
    }

    private fun scanStudentDocument(uri: Uri) {
        studentDocumentUri = uri
        Toast.makeText(this, R.string.student_document_scanning, Toast.LENGTH_SHORT).show()
        StudentDocumentBarcodeReader.scan(
            this,
            uri,
            onSuccess = { barcode ->
                val layout = findViewById<TextInputLayout>(R.id.tilAcademicBarcode)
                layout.visibility = View.VISIBLE
                layout.error = null
                findViewById<TextInputEditText>(R.id.etAcademicBarcode).setText(barcode)
                findViewById<MaterialButton>(R.id.btnAcademicBarcodeManual).visibility = View.GONE
                Toast.makeText(this, R.string.student_document_scan_success, Toast.LENGTH_SHORT).show()
            },
            onFailure = { showManualBarcode(R.string.student_document_scan_failed) },
        )
    }

    private fun showManualBarcode(message: Int? = null) {
        findViewById<TextInputLayout>(R.id.tilAcademicBarcode).visibility = View.VISIBLE
        findViewById<MaterialButton>(R.id.btnAcademicBarcodeManual).visibility = View.VISIBLE
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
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
            val name = if (nameIndex >= 0) cursor.getString(nameIndex) else "transcript"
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
        findViewById<TextView>(R.id.tvAcademicTranscript).text = displayName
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
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
}
