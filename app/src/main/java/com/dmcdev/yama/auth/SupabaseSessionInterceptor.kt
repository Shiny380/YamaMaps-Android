package com.dmcdev.yama.auth

import okhttp3.Interceptor
import okhttp3.Response

class SupabaseSessionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val requestBuilder = chain.request().newBuilder()
        SupabaseAuthRepository.currentAccessToken()?.let { accessToken ->
            requestBuilder.header("Authorization", "Bearer $accessToken")
        }
        return chain.proceed(requestBuilder.build())
    }
}
