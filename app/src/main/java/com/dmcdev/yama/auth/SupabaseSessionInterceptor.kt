package com.dmcdev.yama.auth

import com.dmcdev.yama.utils.getCurrentServerBaseUrl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

internal fun isTrustedServerOrigin(url: HttpUrl, serverBaseUrl: String): Boolean {
    val server = serverBaseUrl.toHttpUrlOrNull() ?: return false
    return url.scheme == server.scheme && url.host == server.host && url.port == server.port
}

class SupabaseSessionInterceptor(
    private val serverBaseUrl: () -> String = ::getCurrentServerBaseUrl,
    private val currentAccessTokenProvider: () -> String? = SupabaseAuthRepository::currentAccessToken,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!isTrustedServerOrigin(request.url, serverBaseUrl())) return chain.proceed(request)
        val requestBuilder = request.newBuilder()
        currentAccessTokenProvider()?.let { accessToken ->
            requestBuilder.header("Authorization", "Bearer $accessToken")
        }
        return chain.proceed(requestBuilder.build())
    }
}
