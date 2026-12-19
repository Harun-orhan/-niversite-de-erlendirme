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

    @Test
    fun repeatedAndPromotionalSpamIsBlocked() {
        assertTrue(CommentModeration.looksLikeSpam("harika harika harika harika harika harika"))
        assertTrue(CommentModeration.looksLikeSpam("Ücretsiz takipçi için https://a.com adresine gir"))
        assertTrue(CommentModeration.looksLikeSpam("https://a.com https://b.net"))
    }

    @Test
    fun ordinaryDetailedReviewIsNotSpam() {
        assertFalse(
            CommentModeration.looksLikeSpam(
                "Dersin kaynakları yeterliydi ancak sınav kapsamı dönem başında daha açık anlatılabilirdi."
            )
        )
    }
}
