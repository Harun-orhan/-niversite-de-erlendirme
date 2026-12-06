package com.harun.universite_degerlendirme

object SecurityValidators {
    const val MAX_PERSON_NAME = 80
    const val MAX_EMAIL = 254
    const val MAX_BARCODE = 64
    const val MAX_COURSE_CODE = 40
    const val MAX_COURSE_TEXT = 160

    fun isSafeSingleLine(value: String, maxLength: Int, required: Boolean = true): Boolean {
        if (required && value.isBlank()) return false
        if (value.length > maxLength) return false
        return value.none { it == '\u007f' || (it.code < 0x20) }
    }

    fun isValidBarcode(value: String): Boolean =
        value.length in 4..MAX_BARCODE && value.all {
            it in '0'..'9' || it in 'A'..'Z' || it in 'a'..'z'
        }

    fun hasUnsafeControls(value: String): Boolean =
        value.any { it == '\u007f' || (it.code < 0x20 && it != '\n' && it != '\r' && it != '\t') }
}
