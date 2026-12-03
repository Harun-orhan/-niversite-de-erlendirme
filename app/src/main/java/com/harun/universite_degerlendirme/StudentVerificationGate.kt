package com.harun.universite_degerlendirme

import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.google.firebase.firestore.DocumentSnapshot

object StudentVerificationGate {
    fun statusOf(document: DocumentSnapshot, uid: String): String? =
        document.getString("status").takeIf {
            document.exists() && document.getString("authorUid") == uid
        }

    fun proceed(context: Context, status: String?, onApproved: () -> Unit) {
        when (status) {
            "approved" -> onApproved()
            "pending" -> Toast.makeText(
                context,
                R.string.student_verification_pending_message,
                Toast.LENGTH_LONG
            ).show()
            else -> context.startActivity(Intent(context, StudentVerificationActivity::class.java))
        }
    }
}
