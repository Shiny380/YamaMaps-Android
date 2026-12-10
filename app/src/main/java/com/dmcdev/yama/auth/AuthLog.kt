package com.dmcdev.yama.auth

import android.util.Log

internal fun authLogDebug(tag: String, message: String) {
    runCatching { Log.d(tag, message) }
}

internal fun authLogWarn(tag: String, message: String, throwable: Throwable? = null) {
    runCatching {
        if (throwable == null) {
            Log.w(tag, message)
        } else {
            Log.w(tag, "$message (${throwable.javaClass.simpleName})")
        }
    }
}
