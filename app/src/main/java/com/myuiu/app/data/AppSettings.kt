package com.myuiu.app.data

import android.content.Context

class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Ask "Save password?" after signing in to a portal. */
    var offerToSavePasswords: Boolean
        get() = prefs.getBoolean(KEY_OFFER_SAVE, true)
        set(value) = prefs.edit().putBoolean(KEY_OFFER_SAVE, value).apply()

    /** Press the sign-in button automatically after filling a saved login. */
    var autoSignIn: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SIGN_IN, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SIGN_IN, value).apply()

    private companion object {
        const val KEY_OFFER_SAVE = "offer_save_passwords"
        const val KEY_AUTO_SIGN_IN = "auto_sign_in"
    }
}
