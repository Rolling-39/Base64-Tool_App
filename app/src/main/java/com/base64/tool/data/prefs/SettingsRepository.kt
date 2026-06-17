package com.base64.tool.data.prefs

import android.content.Context

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var defaultSaveUri: String?
        get() = prefs.getString(KEY_SAVE_URI, null)
        set(value) = prefs.edit().putString(KEY_SAVE_URI, value).apply()

    companion object {
        private const val PREFS_NAME = "base64_tool_prefs"
        private const val KEY_SAVE_URI = "default_save_uri"

        /** 10 MB threshold for large file warning. */
        const val LARGE_FILE_THRESHOLD = 10L * 1024 * 1024
    }
}
