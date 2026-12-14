package com.harun.universite_degerlendirme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class AppLinksTest {
    @Test
    fun privacyPolicyUrlUsesExpectedSecureAddress() {
        val uri = URI(AppLinks.PRIVACY_POLICY_URL)

        assertEquals("https", uri.scheme)
        assertEquals("harun-orhan.github.io", uri.host)
        assertTrue(uri.path.endsWith("/privacy-policy.html"))
    }
}
