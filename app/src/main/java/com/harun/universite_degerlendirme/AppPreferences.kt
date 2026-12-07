package com.harun.universite_degerlendirme

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object AppPreferences {
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    const val LANGUAGE_TR = "tr"
    const val LANGUAGE_EN = "en"

    private const val PREFS = "pusulakademi_preferences"
    private const val KEY_THEME = "theme"
    private const val KEY_LANGUAGE = "language"

    fun apply(context: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (theme(context)) {
                THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.forLanguageTags(language(context))
        )
    }

    fun theme(context: Context): String = preferences(context)
        .getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM

    fun language(context: Context): String = preferences(context)
        .getString(KEY_LANGUAGE, LANGUAGE_TR) ?: LANGUAGE_TR

    fun setTheme(context: Context, value: String) {
        preferences(context).edit().putString(KEY_THEME, value).apply()
        apply(context)
    }

    fun setLanguage(context: Context, value: String) {
        preferences(context).edit().putString(KEY_LANGUAGE, value).apply()
        apply(context)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
