package com.harun.universite_degerlendirme

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

object StudentScope {
    fun check(university: String, department: String? = null, onComplete: (Boolean) -> Unit) {
        val user = FirebaseAuth.getInstance().currentUser ?: return onComplete(false)
        FirebaseFirestore.getInstance().collection("users").document(user.uid).get()
            .addOnSuccessListener { profile ->
                val sameUniversity = normalize(profile.getString("university").orEmpty()) ==
                    normalize(university)
                val sameDepartment = department == null ||
                    normalize(profile.getString("department").orEmpty()) == normalize(department)
                onComplete(sameUniversity && sameDepartment)
            }
            .addOnFailureListener { onComplete(false) }
    }

    private fun normalize(value: String): String = value
        .lowercase(Locale.forLanguageTag("tr-TR"))
        .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i')
        .replace('ö', 'o').replace('ş', 's').replace('ü', 'u')
        .replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\s+"), " ")
}
