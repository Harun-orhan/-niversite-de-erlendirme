package com.harun.universite_degerlendirme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentModerationTest {
    @Test
    fun cleanAcademicCommentIsAllowed() {
        assertFalse(CommentModeration.containsProhibitedLanguage("Ders anlatımı açık ve faydalıydı."))
        assertFalse(CommentModeration.containsProhibitedLanguage("Şikayetlerimize hızlı dönüş yaptı."))
    }

    @Test
    fun directProfanityIsBlocked() {
        assertTrue(CommentModeration.containsProhibitedLanguage("Bu ders bok gibi."))
        assertTrue(CommentModeration.containsProhibitedLanguage("Siktir git."))
    }

    @Test
    fun obfuscatedProfanityIsBlocked() {
        assertTrue(CommentModeration.containsProhibitedLanguage("s.i.k.t.i.r"))
        assertTrue(CommentModeration.containsProhibitedLanguage("siiiktiiiir"))
        assertTrue(CommentModeration.containsProhibitedLanguage("@mk"))
    }

    @Test
    fun englishProfanityIsBlocked() {
        assertTrue(CommentModeration.containsProhibitedLanguage("This is fucking terrible."))
    }
}
