package com.harun.universite_degerlendirme

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Patterns
import android.view.View
import android.widget.CheckBox
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.security.MessageDigest
import java.io.ByteArrayOutputStream
import java.io.File

class MainActivity : AppCompatActivity() {
    private var transcriptUri: Uri? = null
    private var transcriptMimeType: String = ""
    private var studentDocumentCameraUri: Uri? = null
    private var studentDocumentUri: Uri? = null
    private lateinit var universityCatalog: UniversityCatalog
    private lateinit var departmentService: YokAtlasCatalogService
    private var selectedUniversity: UniversityCatalog.Entry? = null
    private var selectedDepartment: String? = null

    private val transcriptPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) selectRegistrationTranscript(uri)
    }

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
        setContentView(R.layout.activity_main)
        universityCatalog = UniversityCatalog(this)
        departmentService = YokAtlasCatalogService(this)
        setupAcademicSelectors()

        findViewById<MaterialButton>(R.id.btnCreateAccount).setOnClickListener {
            validateRegistrationForm()
        }
        findViewById<MaterialButton>(R.id.btnSelectRegistrationTranscript).setOnClickListener {
            transcriptPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
        }
        findViewById<MaterialButton>(R.id.btnCaptureRegistrationStudentDocument).setOnClickListener {
            captureStudentDocument()
        }
        findViewById<MaterialButton>(R.id.btnSelectRegistrationStudentDocument).setOnClickListener {
            studentDocumentPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
        }
        findViewById<MaterialButton>(R.id.btnManualRegistrationBarcode).setOnClickListener {
            showManualBarcodeEntry()
        }
        findViewById<TextView>(R.id.tvLogin).setOnClickListener { finish() }
    }

    private fun setupAcademicSelectors() {
        val universityInput = findViewById<MaterialAutoCompleteTextView>(R.id.etUniversity)
        val departmentInput = findViewById<MaterialAutoCompleteTextView>(R.id.etDepartment)
        val universities = universityCatalog.all()
        universityInput.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, universities.map { it.name })
        )
        universityInput.setOnItemClickListener { _, _, position, _ ->
            val selectedName = universityInput.adapter.getItem(position).toString()
            val entry = universityCatalog.exactEntry(selectedName) ?: return@setOnItemClickListener
            selectedUniversity = entry
            universityInput.setText(entry.name, false)
            findViewById<TextInputLayout>(R.id.tilUniversity).error = null
            selectedDepartment = null
            departmentInput.setText("", false)
            departmentInput.isEnabled = false
            departmentInput.hint = getString(R.string.registration_departments_loading)
            departmentService.loadDepartments(
                entry.yokId,
                onSuccess = { departments ->
                    val names = departments.map { it.name }.distinct().sorted()
                    departmentInput.setAdapter(
                        ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, names)
                    )
                    departmentInput.isEnabled = names.isNotEmpty()
                    departmentInput.hint = getString(
                        if (names.isEmpty()) R.string.registration_no_departments
                        else R.string.register_department
                    )
                    if (names.isNotEmpty()) departmentInput.showDropDown()
                },
                onError = {
                    departmentInput.isEnabled = false
                    departmentInput.hint = getString(R.string.registration_departments_failed)
                }
            )
        }
        universityInput.setOnClickListener { universityInput.showDropDown() }
        departmentInput.setOnItemClickListener { _, _, position, _ ->
            selectedDepartment = departmentInput.adapter.getItem(position).toString()
            departmentInput.setText(selectedDepartment, false)
            findViewById<TextInputLayout>(R.id.tilDepartment).error = null
        }
        departmentInput.setOnClickListener { departmentInput.showDropDown() }
    }

    private fun validateRegistrationForm() {
        val fields = listOf(
            Triple(R.id.tilName, R.id.etName, R.string.register_name),
            Triple(R.id.tilSurname, R.id.etSurname, R.string.register_surname),
            Triple(R.id.tilEmail, R.id.etEmail, R.string.register_email),
            Triple(R.id.tilPassword, R.id.etPassword, R.string.register_password)
        )

        var isValid = true
        fields.forEach { (layoutId, editTextId, labelId) ->
            val layout = findViewById<TextInputLayout>(layoutId)
            val value = findViewById<TextView>(editTextId).text?.toString()?.trim().orEmpty()
            layout.error = if (value.isBlank()) getString(R.string.error_required, getString(labelId)) else null
            if (value.isBlank()) isValid = false
        }

        val email = findViewById<TextInputEditText>(R.id.etEmail).text?.toString()?.trim().orEmpty()
        if (email.isNotBlank() &&
            (!Patterns.EMAIL_ADDRESS.matcher(email).matches() ||
                email.length > SecurityValidators.MAX_EMAIL)
        ) {
            findViewById<TextInputLayout>(R.id.tilEmail).error = getString(R.string.error_email)
            isValid = false
        }

        listOf(R.id.tilName to R.id.etName, R.id.tilSurname to R.id.etSurname).forEach {
            (layoutId, inputId) ->
            val value = valueOf(inputId)
            if (!SecurityValidators.isSafeSingleLine(value, SecurityValidators.MAX_PERSON_NAME)) {
                findViewById<TextInputLayout>(layoutId).error = getString(R.string.error_invalid_text)
                isValid = false
            }
        }

        val universityInput = valueOf(R.id.etUniversity)
        val departmentInput = valueOf(R.id.etDepartment)
        val academicFieldsProvided = universityInput.isNotBlank() || departmentInput.isNotBlank()
        val academicPairComplete = universityInput.isNotBlank() && departmentInput.isNotBlank()
        val validUniversity = selectedUniversity?.takeIf {
            universityCatalog.normalize(it.name) == universityCatalog.normalize(universityInput)
        }
        findViewById<TextInputLayout>(R.id.tilUniversity).error = null
        findViewById<TextInputLayout>(R.id.tilDepartment).error = null
        if (academicFieldsProvided && !academicPairComplete) {
            val message = getString(R.string.registration_academic_pair_required)
            if (universityInput.isBlank()) findViewById<TextInputLayout>(R.id.tilUniversity).error = message
            if (departmentInput.isBlank()) findViewById<TextInputLayout>(R.id.tilDepartment).error = message
            isValid = false
        } else if (academicPairComplete && validUniversity == null) {
            findViewById<TextInputLayout>(R.id.tilUniversity).error =
                getString(R.string.registration_invalid_university)
            isValid = false
        }
        if (academicPairComplete && (selectedDepartment == null ||
            universityCatalog.normalize(selectedDepartment.orEmpty()) !=
            universityCatalog.normalize(departmentInput)
        )) {
            findViewById<TextInputLayout>(R.id.tilDepartment).error =
                getString(R.string.registration_invalid_department)
            isValid = false
        }

        val password = findViewById<TextInputEditText>(R.id.etPassword).text?.toString().orEmpty()
        if (password.isNotBlank() && password.length < 8) {
            findViewById<TextInputLayout>(R.id.tilPassword).error = getString(R.string.error_password_length)
            isValid = false
        }

        val consent = findViewById<CheckBox>(R.id.cbConsent)
        consent.error = if (consent.isChecked) null else getString(R.string.error_consent)
        if (!consent.isChecked) isValid = false

        val barcode = valueOf(R.id.etBarcode)
        val hasTranscript = transcriptUri != null
        val hasAcademicProfile = academicPairComplete && validUniversity != null &&
            selectedDepartment != null &&
            universityCatalog.normalize(selectedDepartment.orEmpty()) ==
            universityCatalog.normalize(departmentInput)
        findViewById<TextInputLayout>(R.id.tilBarcode).error = null
        if ((hasAcademicProfile || hasTranscript) && barcode.isBlank()) {
            showManualBarcodeEntry()
            findViewById<TextInputLayout>(R.id.tilBarcode).error =
                getString(
                    if (hasAcademicProfile) R.string.registration_academic_barcode_required
                    else R.string.verification_barcode_required
                )
            isValid = false
        }
        if ((hasAcademicProfile || hasTranscript) && studentDocumentUri == null) {
            Toast.makeText(this, R.string.student_document_required, Toast.LENGTH_LONG).show()
            isValid = false
        }
        if (barcode.isNotBlank() && !SecurityValidators.isValidBarcode(barcode)) {
            findViewById<TextInputLayout>(R.id.tilBarcode).error =
                getString(R.string.verification_barcode_invalid)
            isValid = false
        }
        if (hasTranscript &&
            !findViewById<CheckBox>(R.id.cbRegistrationTranscriptRedacted).isChecked
        ) {
            Toast.makeText(this, R.string.registration_transcript_redaction_required, Toast.LENGTH_LONG).show()
            isValid = false
        }

        if (isValid) {
            createFirebaseAccount()
        }
    }

    private fun createFirebaseAccount() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            Toast.makeText(this, R.string.firebase_not_configured, Toast.LENGTH_LONG).show()
            return
        }

        val barcode = valueOf(R.id.etBarcode)
        val university = selectedUniversity?.name.takeIf { valueOf(R.id.etUniversity).isNotBlank() }.orEmpty()
        val department = selectedDepartment.takeIf { valueOf(R.id.etDepartment).isNotBlank() }.orEmpty()
        val hasAcademicProfile = university.isNotBlank() && department.isNotBlank()
        val wantsStudentVerification = barcode.isNotBlank() &&
            transcriptUri != null && studentDocumentUri != null
        val transcriptBytes = if (wantsStudentVerification) {
            readDocumentWithinLimit(transcriptUri!!)
        } else null
        if (wantsStudentVerification &&
            (transcriptBytes == null ||
                !DocumentSecurity.hasValidSignature(transcriptBytes, transcriptMimeType))
        ) {
                Toast.makeText(this, R.string.invalid_transcript, Toast.LENGTH_LONG).show()
                return
        }
        val studentDocument = if (wantsStudentVerification) {
            StudentDocumentEvidence.prepare(this, studentDocumentUri!!)
        } else null
        if (wantsStudentVerification && studentDocument == null) {
            Toast.makeText(this, R.string.student_document_invalid, Toast.LENGTH_LONG).show()
            return
        }
        val email = valueOf(R.id.etEmail)
        // Şifrelerde baştaki/sondaki boşluklar da geçerli karakterdir. Kayıt ve
        // giriş işlemlerinin aynı değeri Firebase'e göndermesi için kırpma yapma.
        val password = findViewById<TextInputEditText>(R.id.etPassword)
            .text?.toString().orEmpty()
        val createButton = findViewById<MaterialButton>(R.id.btnCreateAccount)
        createButton.isEnabled = false
        createButton.setText(R.string.registration_loading)

        val auth = FirebaseAuth.getInstance()
        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                val user = result.user ?: return@addOnSuccessListener
                val profile = hashMapOf<String, Any>(
                    "uid" to user.uid,
                    "name" to valueOf(R.id.etName),
                    "surname" to valueOf(R.id.etSurname),
                    "email" to email.lowercase(),
                    "university" to university,
                    "department" to department,
                    "isStudentVerified" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )

                val db = FirebaseFirestore.getInstance()
                val verificationId = ReviewKeys.emailHash(user.email.orEmpty())
                db.runBatch { batch ->
                    if (hasAcademicProfile && barcode.isNotBlank()) {
                        profile["studentBarcodeHash"] = sha256(barcode.uppercase())
                    }
                    if (wantsStudentVerification && transcriptBytes != null && studentDocument != null) {
                        val barcodeHash = sha256(barcode.uppercase())
                        val verification = hashMapOf(
                            "authorUid" to user.uid,
                            "studentBarcodeHash" to barcodeHash,
                            "studentDocumentBase64" to Base64.encodeToString(studentDocument.bytes, Base64.NO_WRAP),
                            "studentDocumentContentType" to studentDocument.contentType,
                            "studentDocumentSizeBytes" to studentDocument.bytes.size,
                            "transcriptBase64" to Base64.encodeToString(transcriptBytes, Base64.NO_WRAP),
                            "transcriptContentType" to transcriptMimeType,
                            "transcriptSizeBytes" to transcriptBytes.size,
                            "privacyConfirmed" to true,
                            "status" to "pending",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(
                            db.collection("studentVerificationDocuments").document(verificationId),
                            verification
                        )
                    }
                    batch.set(db.collection("users").document(user.uid), profile)
                }
                    .addOnSuccessListener {
                        user.sendEmailVerification().addOnCompleteListener { verificationTask ->
                            auth.signOut()
                            val message = if (verificationTask.isSuccessful) {
                                R.string.registration_success
                            } else {
                                R.string.registration_success_verification_failed
                            }
                            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                            startActivity(Intent(this, LoginActivity::class.java).putExtra("registered_email", email))
                            finish()
                        }
                    }
                    .addOnFailureListener {
                        user.delete()
                        restoreRegisterButton(createButton)
                        Toast.makeText(
                            this,
                            "Profil kaydedilemedi: ${it.message ?: "Bilinmeyen Firebase hatası"}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .addOnFailureListener { error ->
                restoreRegisterButton(createButton)
                val message = when {
                    error.message?.contains("email address is already", ignoreCase = true) == true ->
                        getString(R.string.registration_email_in_use)
                    error.message?.contains("password", ignoreCase = true) == true ->
                        getString(R.string.registration_weak_password)
                    else -> getString(R.string.registration_failed)
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
    }

    private fun selectRegistrationTranscript(uri: Uri) {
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
        findViewById<TextView>(R.id.tvSelectedRegistrationTranscript).text =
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
                val barcodeLayout = findViewById<TextInputLayout>(R.id.tilBarcode)
                barcodeLayout.visibility = View.VISIBLE
                barcodeLayout.error = null
                findViewById<TextInputEditText>(R.id.etBarcode).setText(barcode)
                findViewById<MaterialButton>(R.id.btnManualRegistrationBarcode).visibility = View.GONE
                Toast.makeText(this, R.string.student_document_scan_success, Toast.LENGTH_SHORT).show()
            },
            onFailure = {
                setStudentDocumentButtonsEnabled(true)
                showManualBarcodeEntry(R.string.student_document_scan_failed)
            },
        )
    }

    private fun showManualBarcodeEntry(messageId: Int? = null) {
        findViewById<TextInputLayout>(R.id.tilBarcode).visibility = View.VISIBLE
        findViewById<MaterialButton>(R.id.btnManualRegistrationBarcode).visibility = View.VISIBLE
        if (messageId != null) Toast.makeText(this, messageId, Toast.LENGTH_LONG).show()
    }

    private fun setStudentDocumentButtonsEnabled(enabled: Boolean) {
        findViewById<MaterialButton>(R.id.btnCaptureRegistrationStudentDocument).isEnabled = enabled
        findViewById<MaterialButton>(R.id.btnSelectRegistrationStudentDocument).isEnabled = enabled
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

    private fun restoreRegisterButton(button: MaterialButton) {
        button.isEnabled = true
        button.setText(R.string.register_create_account)
    }

    private fun valueOf(id: Int): String =
        findViewById<TextView>(id).text?.toString()?.trim().orEmpty()

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }

}
