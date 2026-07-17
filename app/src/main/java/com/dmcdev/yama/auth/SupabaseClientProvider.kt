package com.dmcdev.yama.auth

import android.content.Context
import com.dmcdev.yama.BuildConfig
import com.dmcdev.yama.utils.getCurrentServerBaseUrl
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp

object SupabaseClientProvider {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var client: SupabaseClient? = null

    @Volatile
    private var configuredBaseUrl: String? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        ensureClient()
    }

    fun reset() {
        client = null
        configuredBaseUrl = null
    }

    fun isConfigured(): Boolean = configuredSupabasePublishableKey().isNotBlank()

    fun clientOrNull(): SupabaseClient? = ensureClient()

    fun hasPersistedSession(): Boolean {
        val context = appContext ?: return false
        return SupabaseSecureSessionManager(context).hasPersistedSession()
    }

    fun requireClient(): SupabaseClient {
        return ensureClient()
            ?: throw SupabaseConfigurationException("SUPABASE_PUBLISHABLE_KEY blank")
    }

    private fun ensureClient(): SupabaseClient? {
        if (!isConfigured()) return null
        val context = appContext ?: return null
        val baseUrl = getCurrentServerBaseUrl()
        client.takeIf { configuredBaseUrl == baseUrl }?.let { return it }
        synchronized(this) {
            client.takeIf { configuredBaseUrl == baseUrl }?.let { return it }
            return buildClient(context, baseUrl).also { rebuiltClient ->
                client = rebuiltClient
                configuredBaseUrl = baseUrl
            }
        }
    }

    private fun buildClient(context: Context, baseUrl: String): SupabaseClient {
        val sessionManager = SupabaseSecureSessionManager(context)
        return createSupabaseClient(
            supabaseUrl = baseUrl,
            supabaseKey = configuredSupabasePublishableKey(),
        ) {
            httpEngine = OkHttp.create()
            install(Auth) {
                alwaysAutoRefresh = true
                autoLoadFromStorage = false
                autoSaveToStorage = true
                this.sessionManager = sessionManager
            }
            install(Postgrest)
            install(Storage)
            install(Realtime)
        }
    }

    private fun configuredSupabasePublishableKey(): String =
        BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()
}

class SupabaseConfigurationException(message: String) : Exception(message)
