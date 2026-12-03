package com.harun.universite_degerlendirme

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

object AdminAccess {
    private const val BOOTSTRAP_ADMIN_HASH =
        "195a1c56aec45544163f2c32b68ee72cfa8338a960a962808aa88d793f3fb3a7"

    fun ensureAndCheck(onComplete: (Boolean) -> Unit) {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return onComplete(false)
        val email = user.email.orEmpty()
        if (!user.isEmailVerified || email.isBlank()) return onComplete(false)

        val emailHash = ReviewKeys.emailHash(email)
        val reference = FirebaseFirestore.getInstance()
            .collection("systemAdmins")
            .document(emailHash)

        reference.get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.exists()) {
                    onComplete(true)
                } else if (emailHash == BOOTSTRAP_ADMIN_HASH) {
                    reference.set(
                        mapOf(
                            "emailHash" to emailHash,
                            "createdByUid" to user.uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).addOnSuccessListener { onComplete(true) }
                        .addOnFailureListener { onComplete(false) }
                } else {
                    onComplete(false)
                }
            }
            .addOnFailureListener { onComplete(false) }
    }
}
