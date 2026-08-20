package com.dmcdev.yama.subscriptions

import android.app.Activity
import android.content.Intent
import androidx.core.net.toUri
import com.dmcdev.yama.BuildConfig
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface GoogleSubscriptionManagementResult {
    data object Opened : GoogleSubscriptionManagementResult
    data class Failure(val message: String) : GoogleSubscriptionManagementResult
}

fun interface GoogleSubscriptionManagementLauncher {
    fun launch(activity: Activity, productId: String): GoogleSubscriptionManagementResult
}

object AndroidGoogleSubscriptionManagementLauncher : GoogleSubscriptionManagementLauncher {
    override fun launch(activity: Activity, productId: String): GoogleSubscriptionManagementResult {
        val normalizedProductId = productId.trim()
        if (normalizedProductId.isEmpty()) {
            return GoogleSubscriptionManagementResult.Failure(
                "Subscription management is unavailable right now."
            )
        }
        val uri = googleSubscriptionManagementUrl(
            normalizedProductId,
            BuildConfig.APPLICATION_ID,
        ).toUri()
        val intent = Intent(Intent.ACTION_VIEW, uri)
        if (intent.resolveActivity(activity.packageManager) == null) {
            return GoogleSubscriptionManagementResult.Failure(
                "Subscription management is unavailable right now."
            )
        }
        return runCatching {
            activity.startActivity(intent)
            GoogleSubscriptionManagementResult.Opened
        }.getOrElse {
            GoogleSubscriptionManagementResult.Failure(
                "Google Play could not open subscription management. Please try again."
            )
        }
    }
}

internal fun googleSubscriptionManagementUrl(productId: String, packageName: String): String {
    val encodedProductId = URLEncoder.encode(productId, StandardCharsets.UTF_8.name())
    val encodedPackageName = URLEncoder.encode(packageName, StandardCharsets.UTF_8.name())
    return "https://play.google.com/store/account/subscriptions?sku=$encodedProductId&package=$encodedPackageName"
}
