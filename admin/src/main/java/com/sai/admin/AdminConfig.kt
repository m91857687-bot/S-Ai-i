package com.sai.admin

import android.content.Context

object AdminConfig {
    val ownerEmail: String
        get() = BuildConfig.ADMIN_OWNER_EMAIL.trim().ifEmpty { "m70856991@gmail.com" }

    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val defaultGatewayUrl: String
        get() = BuildConfig.S_AI_ADMIN_GATEWAY_URL.trim().trimEnd('/')

    val isSupabaseConfigured: Boolean
        get() = supabaseUrl.startsWith("https://") && supabaseAnonKey.isNotEmpty()

    fun isAuthorizedOwnerEmail(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase().orEmpty()
        return normalized.isNotEmpty() && normalized == ownerEmail.lowercase()
    }

    fun normalizeGatewayUrl(raw: String): String? {
        val cleaned = raw.trim().trimEnd('/')
        if (!cleaned.startsWith("https://") && !cleaned.startsWith("http://")) return null
        return cleaned
    }
}

class AdminPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadGatewayUrl(): String {
        val saved = prefs.getString(KEY_GATEWAY_URL, null)?.trim()?.trimEnd('/')
        return if (!saved.isNullOrBlank()) saved else AdminConfig.defaultGatewayUrl
    }

    fun saveGatewayUrl(url: String) {
        val normalized = AdminConfig.normalizeGatewayUrl(url) ?: return
        prefs.edit().putString(KEY_GATEWAY_URL, normalized).apply()
    }

    private companion object {
        const val PREFS_NAME = "sai_admin_prefs"
        const val KEY_GATEWAY_URL = "gateway_url"
    }
}
