package com.harun.universite_degerlendirme

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

class PusulApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPreferences.apply(this)
        FirebaseApp.initializeApp(this)
        NotificationRegistrar.createChannel(this)
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        // Debug secret'in Logcat'e hemen yazılması için token isteğini başlatır.
        appCheck.getAppCheckToken(false)
    }
}
