package com.example.mapapp.utils

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class ServerConnectionMonitor(
    serverBaseUrl: String,
) {
    private val _trackedServerUrl = MutableStateFlow(serverBaseUrl.toHttpUrlOrNull())
    private val _hasConnectionIssue = MutableStateFlow(false)

    val hasConnectionIssue: StateFlow<Boolean> = _hasConnectionIssue.asStateFlow()

    fun updateTrackedServerBaseUrl(serverBaseUrl: String) {
        _trackedServerUrl.value = serverBaseUrl.toHttpUrlOrNull()
        _hasConnectionIssue.value = false
    }

    fun reportConnectionFailure() {
        _hasConnectionIssue.value = true
    }

    fun reportConnectionSuccess() {
        _hasConnectionIssue.value = false
    }

    internal fun tracks(url: HttpUrl): Boolean {
        val serverUrl = _trackedServerUrl.value ?: return false
        return url.isHttps == serverUrl.isHttps &&
                url.host == serverUrl.host &&
                url.port == serverUrl.port
    }
}

class ServerConnectionTrackingInterceptor(
    private val monitor: ServerConnectionMonitor,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val isTrackedRequest = monitor.tracks(request.url)

        return try {
            chain.proceed(request).also { response ->
                if (isTrackedRequest) {
                    monitor.reportConnectionSuccess()
                }
            }
        } catch (exception: IOException) {
            if (isTrackedRequest) {
                if (exception.message != "Canceled") {
                    monitor.reportConnectionFailure()
                }
            }
            throw exception
        }
    }
}
