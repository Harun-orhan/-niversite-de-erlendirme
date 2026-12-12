package com.harun.universite_degerlendirme

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging

object NotificationRegistrar {
    const val CHANNEL_ID = "pusul_updates"
    private const val PERMISSION_REQUEST = 2401

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_description)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun requestPermissionIfNeeded(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                PERMISSION_REQUEST
            )
        }
    }

    fun registerCurrentToken() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            saveToken(user.uid, token)
        }.addOnFailureListener { error ->
            SafeLog.error("NotificationRegistrar", "FCM token could not be loaded", error)
        }
    }

    fun saveToken(uid: String, token: String) {
        if (token.isBlank()) return
        FirebaseFirestore.getInstance().collection("notificationTokens").document(uid)
            .set(
                mapOf(
                    "ownerUid" to uid,
                    "token" to token,
                    "platform" to "android",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .addOnFailureListener { error ->
                SafeLog.error("NotificationRegistrar", "FCM token could not be saved", error)
            }
    }

    fun unregisterCurrentToken(onComplete: () -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            onComplete()
            return
        }
        FirebaseFirestore.getInstance().collection("notificationTokens").document(uid)
            .delete()
            .addOnCompleteListener { onComplete() }
    }
}
