package com.example.mytranscribeapp.data.preferences

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServerSettings @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var host: String
        get() = prefs.getString(KEY_HOST, DEFAULT_HOST)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_HOST
        set(value) {
            val sanitized = sanitize(value)
            prefs.edit { putString(KEY_HOST, sanitized) }
        }

    private fun sanitize(raw: String): String = raw.trim()
        .removePrefix("http://")
        .removePrefix("https://")
        .trimEnd('/')
        .ifBlank { DEFAULT_HOST }

    companion object {

        const val DEFAULT_HOST = "192.168.137.1"

        const val PORT = 8000

        private const val PREFS_NAME = "transcribe_settings"
        private const val KEY_HOST = "server_host"
    }
}
