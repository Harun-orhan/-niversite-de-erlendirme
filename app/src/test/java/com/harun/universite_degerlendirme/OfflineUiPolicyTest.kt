package com.harun.universite_degerlendirme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineUiPolicyTest {
    @Test
    fun `refreshes only when a lost connection returns`() {
        assertTrue(OfflineUiPolicy.shouldRefresh(previousOnline = false, currentOnline = true))
        assertFalse(OfflineUiPolicy.shouldRefresh(previousOnline = null, currentOnline = true))
        assertFalse(OfflineUiPolicy.shouldRefresh(previousOnline = true, currentOnline = true))
        assertFalse(OfflineUiPolicy.shouldRefresh(previousOnline = true, currentOnline = false))
    }

    @Test
    fun `online-only features follow connection state`() {
        assertTrue(OfflineUiPolicy.canOpenOnlineFeature(online = true))
        assertFalse(OfflineUiPolicy.canOpenOnlineFeature(online = false))
    }
}
