package com.ammar.aiscanner.util

import android.content.Context
import java.security.MessageDigest

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) { sp.edit().putBoolean("onboarded", v).apply() }

    var geminiKey: String
        get() = sp.getString("gemini_key", "").orEmpty()
        set(v) { sp.edit().putString("gemini_key", v).apply() }

    var geminiModel: String
        get() = sp.getString("gemini_model", DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }
        set(v) { sp.edit().putString("gemini_model", v).apply() }

    var autoBackup: Boolean
        get() = sp.getBoolean("auto_backup", false)
        set(v) { sp.edit().putBoolean("auto_backup", v).apply() }

    var lastBackup: Long
        get() = sp.getLong("last_backup", 0L)
        set(v) { sp.edit().putLong("last_backup", v).apply() }

    val hasPin: Boolean get() = sp.contains("pin_hash")

    fun setPin(pin: String) { sp.edit().putString("pin_hash", hash(pin)).apply() }

    fun checkPin(pin: String): Boolean = sp.getString("pin_hash", null) == hash(pin)

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(("aiscan:$s").toByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
    }
}
