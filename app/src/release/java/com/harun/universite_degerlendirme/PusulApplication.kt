package com.harun.universite_degerlendirme

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

class PusulApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPreferences.apply(this)
        FirebaseApp.initializeApp(this)
        NotificationRegistrar.createChannel(this)
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
    }
}
