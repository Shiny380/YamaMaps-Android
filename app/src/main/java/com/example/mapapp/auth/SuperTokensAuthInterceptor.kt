package com.example.mapapp.auth

import okhttp3.Interceptor
import okhttp3.Response

class SuperTokensAuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val requestBuilder = chain.request().newBuilder()
            .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)

        UserManager.getAccessToken()?.let { accessToken ->
            requestBuilder.header("Authorization", "Bearer $accessToken")
        }

        val response = chain.proceed(requestBuilder.build())
        UserManager.updateTokensFromHeaders(response.headers)
        return response
    }
}
