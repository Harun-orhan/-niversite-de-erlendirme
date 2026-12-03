package com.harun.universite_degerlendirme

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

object StudentVerificationLinker {
    enum class Result {
        NO_DOCUMENT,
        CURRENT_OR_LINKED,
        EMAIL_VERIFICATION_REQUIRED,
        FAILED
    }

    fun relinkIfNeeded(onComplete: (Result) -> Unit) {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return onComplete(Result.FAILED)
        val email = user.email.orEmpty()
        if (email.isBlank()) return onComplete(Result.FAILED)

        val database = FirebaseFirestore.getInstance()
        val document = database.collection("studentVerificationDocuments")
            .document(ReviewKeys.emailHash(email))

        document.get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onComplete(Result.NO_DOCUMENT)
                    return@addOnSuccessListener
                }
                if (snapshot.getString("authorUid") == user.uid) {
                    onComplete(Result.CURRENT_OR_LINKED)
                    return@addOnSuccessListener
                }
                if (!user.isEmailVerified) {
                    onComplete(Result.EMAIL_VERIFICATION_REQUIRED)
                    return@addOnSuccessListener
                }

                // Firestore kuralındaki email_verified bilgisinin güncel olması
                // için yeni kimlik belirteci alındıktan sonra sahipliği taşı.
                user.getIdToken(true)
                    .addOnSuccessListener {
                        database.runTransaction { transaction ->
                            val latest = transaction.get(document)
                            if (latest.exists() && latest.getString("authorUid") != user.uid) {
                                transaction.update(
                                    document,
                                    mapOf(
                                        "authorUid" to user.uid,
                                        "status" to "resubmission_required",
                                        "relinkedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }.addOnSuccessListener {
                            onComplete(Result.CURRENT_OR_LINKED)
                        }.addOnFailureListener {
                            onComplete(Result.FAILED)
                        }
                    }
                    .addOnFailureListener {
                        onComplete(Result.FAILED)
                    }
            }
            .addOnFailureListener {
                onComplete(Result.FAILED)
            }
    }
}
