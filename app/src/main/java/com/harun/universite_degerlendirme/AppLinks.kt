package com.harun.universite_degerlendirme

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object AppLinks {
    const val PRIVACY_POLICY_URL =
        "https://harun-orhan.github.io/-niversite-de-erlendirme/privacy-policy.html"

    fun openPrivacyPolicy(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.privacy_policy_open_failed, Toast.LENGTH_LONG).show()
        }
    }
}
