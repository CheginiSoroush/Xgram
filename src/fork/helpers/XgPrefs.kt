package com.xgram.helpers

import android.content.Context
import android.content.SharedPreferences
import org.telegram.messenger.ApplicationLoader

object XgPrefs {
    @JvmStatic
    fun of(name: String): SharedPreferences = ApplicationLoader.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
}
