package com.harun.universite_degerlendirme

import android.util.Log

object SafeLog {
    fun error(tag: String, message: String, error: Throwable? = null) {
        if (BuildConfig.DEBUG) Log.e(tag, message, error)
    }
}
