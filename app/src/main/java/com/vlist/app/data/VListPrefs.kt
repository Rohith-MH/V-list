package com.vlist.app.data

import android.content.Context
import android.content.SharedPreferences

enum class TextSizeOption(val key: String, val label: String, val sp: Float) {
    NORMAL("normal", "Normal", 18f),
    LARGE("large", "Large", 21f),
    LARGER("larger", "Larger", 24f),
    LARGEST("largest", "Largest", 28f);

    companion object {
        fun fromKey(key: String?): TextSizeOption {
            return entries.firstOrNull { it.key == key } ?: NORMAL
        }
    }
}

/**
 * Persists widget text size and temporary edit-mode expiry in SharedPreferences.
 */
class VListPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTextSize(): TextSizeOption {
        return TextSizeOption.fromKey(prefs.getString(KEY_TEXT_SIZE, TextSizeOption.NORMAL.key))
    }

    fun setTextSize(option: TextSizeOption) {
        prefs.edit().putString(KEY_TEXT_SIZE, option.key).apply()
    }

    fun getEditModeExpiresAt(): Long {
        return prefs.getLong(KEY_EDIT_EXPIRES_AT, 0L)
    }

    fun setEditModeExpiresAt(expiresAtMillis: Long) {
        prefs.edit().putLong(KEY_EDIT_EXPIRES_AT, expiresAtMillis).apply()
    }

    fun isEditModeActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return getEditModeExpiresAt() > nowMillis
    }

    fun clearEditMode() {
        prefs.edit().remove(KEY_EDIT_EXPIRES_AT).apply()
    }

    companion object {
        private const val PREFS_NAME = "vlist_prefs"
        private const val KEY_TEXT_SIZE = "text_size"
        private const val KEY_EDIT_EXPIRES_AT = "edit_mode_expires_at"
    }
}
