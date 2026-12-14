package com.harun.universite_degerlendirme

import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Checks Google Play for a newer release and hands the installation UI back to Play.
 * The API intentionally stays silent for APK installs because update ownership belongs
 * to the Play account and testing track from which the app was installed.
 */
class InAppUpdateCoordinator(
    private val activity: AppCompatActivity,
    private val updateFlowLauncher: ActivityResultLauncher<IntentSenderRequest>,
    private val updateManager: AppUpdateManager = AppUpdateManagerFactory.create(activity)
) {
    private var checkStarted = false
    private var promptVisible = false

    fun checkForUpdate() {
        if (checkStarted) return
        checkStarted = true
        updateManager.appUpdateInfo.addOnSuccessListener(::handleUpdateInfo)
    }

    fun resumeInterruptedUpdate() {
        updateManager.appUpdateInfo.addOnSuccessListener { info ->
            if (UpdatePromptPolicy.shouldResume(info.updateAvailability())) {
                startImmediateUpdate(info)
            }
        }
    }

    private fun handleUpdateInfo(info: AppUpdateInfo) {
        val immediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
        if (!UpdatePromptPolicy.shouldOffer(info.updateAvailability(), immediateAllowed)) return
        showUpdatePrompt(info)
    }

    private fun showUpdatePrompt(info: AppUpdateInfo) {
        if (promptVisible || activity.isFinishing || activity.isDestroyed) return
        promptVisible = true
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_available_title)
            .setMessage(R.string.update_available_message)
            .setPositiveButton(R.string.update_on_google_play) { _, _ ->
                startImmediateUpdate(info)
            }
            .setNegativeButton(R.string.update_later, null)
            .setOnDismissListener { promptVisible = false }
            .show()
    }

    private fun startImmediateUpdate(info: AppUpdateInfo) {
        val started = runCatching {
            updateManager.startUpdateFlowForResult(
                info,
                updateFlowLauncher,
                AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE)
            )
        }.getOrDefault(false)
        if (!started) {
            Toast.makeText(activity, R.string.update_start_failed, Toast.LENGTH_LONG).show()
        }
    }
}

internal object UpdatePromptPolicy {
    fun shouldOffer(availability: Int, immediateAllowed: Boolean): Boolean =
        availability == UpdateAvailability.UPDATE_AVAILABLE && immediateAllowed

    fun shouldResume(availability: Int): Boolean =
        availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
}
