package com.harun.universite_degerlendirme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityValidatorsTest {
    @Test
    fun safeSingleLineRejectsControlsAndOversizedInput() {
        assertTrue(SecurityValidators.isSafeSingleLine("Harun Orhan", 80))
        assertFalse(SecurityValidators.isSafeSingleLine("Harun\u0000Orhan", 80))
        assertFalse(SecurityValidators.isSafeSingleLine("a".repeat(81), 80))
    }

    @Test
    fun barcodeAcceptsYokLettersAndDigitsWithinLimit() {
        assertTrue(SecurityValidators.isValidBarcode("123456789"))
        assertTrue(SecurityValidators.isValidBarcode("YOKOG7R9A2"))
        assertFalse(SecurityValidators.isValidBarcode("YOK-1234"))
        assertFalse(SecurityValidators.isValidBarcode("123"))
    }

    @Test
    fun documentSignaturesAndExtensionsMustMatch() {
        val pdf = "%PDF-1.7\nexample\n%%EOF\n".toByteArray(Charsets.US_ASCII)
        assertTrue(DocumentSecurity.hasValidSignature(pdf, "application/pdf"))
        assertFalse(DocumentSecurity.hasValidSignature(pdf, "image/png"))
        assertTrue(DocumentSecurity.fileNameMatchesMime("transkript.PDF", "application/pdf"))
        assertFalse(DocumentSecurity.fileNameMatchesMime("transkript.exe", "application/pdf"))
    }
}
