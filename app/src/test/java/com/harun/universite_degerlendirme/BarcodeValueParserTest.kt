package com.harun.universite_degerlendirme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarcodeValueParserTest {
    @Test
    fun extractsPlainBarcode() {
        assertEquals("1234567890", BarcodeValueParser.extract("1234567890"))
    }

    @Test
    fun extractsLongestNumericValueFromQrUrl() {
        assertEquals(
            "987654321012",
            BarcodeValueParser.extract("https://turkiye.gov.tr/belge?barkod=987654321012&yil=2026"),
        )
    }

    @Test
    fun prefersYokDocumentCodeInsteadOfTurkishIdentityNumber() {
        assertEquals(
            "YOKOG7R9A2",
            BarcodeValueParser.extract("T.C. 12345678901 Belge No: YOKOG7R9A2"),
        )
    }

    @Test
    fun rejectsValueWithoutUsableNumericCode() {
        assertNull(BarcodeValueParser.extract("ogrenci-belgesi"))
    }
}
