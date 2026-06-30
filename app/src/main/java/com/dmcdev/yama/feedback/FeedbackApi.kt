package com.dmcdev.yama.feedback

import com.dmcdev.yama.auth.SupabaseAuthRepository
import com.dmcdev.yama.auth.SupabaseClientProvider
import io.github.jan.supabase.exceptions.BadRequestRestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.exceptions.UnauthorizedRestException
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val FEEDBACK_TABLE = "feedback_submissions"
private const val MIN_FEEDBACK_LENGTH = 20
private const val FEEDBACK_TOO_SHORT_MESSAGE = "Feedback must be more than 20 characters."

suspend fun submitFeedback(
    name: String?,
    email: String?,
    feedback: String,
) {
    val trimmedFeedback = feedback.trim()
    validateFeedbackText(trimmedFeedback)

    if (
        SupabaseAuthRepository.currentUser() == null ||
        SupabaseAuthRepository.currentAccessToken().isNullOrBlank()
    ) {
        throw Exception("Sign in required to submit feedback.")
    }

    val client = SupabaseClientProvider.requireClient()
    val payload = buildJsonObject {
        name?.trim()?.ifBlank { null }?.let { put("name", it) }
        email?.trim()?.ifBlank { null }?.let { put("email", it) }
        put("feedback", trimmedFeedback)
    }

    try {
        client.from(FEEDBACK_TABLE).insert(payload)
    } catch (e: UnauthorizedRestException) {
        throw Exception("Session expired. Sign in again.", e)
    } catch (e: BadRequestRestException) {
        throw Exception(e.userMessage(), e)
    } catch (e: RestException) {
        throw Exception(e.userMessage(), e)
    }
}

internal fun validateFeedbackText(feedback: String) {
    if (feedback.trim().length <= MIN_FEEDBACK_LENGTH) {
        throw IllegalArgumentException(FEEDBACK_TOO_SHORT_MESSAGE)
    }
}

private fun RestException.userMessage(): String {
    return description?.ifBlank { "Unable to submit feedback." }
        ?: "Unable to submit feedback."
}
