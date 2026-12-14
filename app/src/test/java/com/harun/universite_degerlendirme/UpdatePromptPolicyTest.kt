package com.harun.universite_degerlendirme

import com.google.android.play.core.install.model.UpdateAvailability
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePromptPolicyTest {
    @Test
    fun `offers update only when a Play update and immediate flow are available`() {
        assertTrue(
            UpdatePromptPolicy.shouldOffer(
                UpdateAvailability.UPDATE_AVAILABLE,
                immediateAllowed = true
            )
        )
        assertFalse(
            UpdatePromptPolicy.shouldOffer(
                UpdateAvailability.UPDATE_AVAILABLE,
                immediateAllowed = false
            )
        )
        assertFalse(
            UpdatePromptPolicy.shouldOffer(
                UpdateAvailability.UPDATE_NOT_AVAILABLE,
                immediateAllowed = true
            )
        )
    }

    @Test
    fun `resumes only an interrupted developer-triggered update`() {
        assertTrue(
            UpdatePromptPolicy.shouldResume(
                UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            )
        )
        assertFalse(UpdatePromptPolicy.shouldResume(UpdateAvailability.UPDATE_AVAILABLE))
    }
}
