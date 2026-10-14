package com.dmcdev.yama.profile

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

private const val PROFILE_TABLE = "profiles"
private const val PROFILE_AVATAR_BUCKET = "avatars"
private val PROFILE_COLUMNS = Columns.raw(
    "id,username,display_name,avatar_path,bio,website_url",
)

internal sealed class ProfileRepositoryException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class UsernameTaken(cause: Throwable? = null) :
        ProfileRepositoryException("That username is already taken.", cause)

    class ReservedUsername(cause: Throwable? = null) :
        ProfileRepositoryException("That username is reserved.", cause)

    class ProfileAlreadyExists(cause: Throwable? = null) :
        ProfileRepositoryException("A profile already exists for this account.", cause)

    class InvalidProfile(cause: Throwable? = null) :
        ProfileRepositoryException("The profile details are invalid.", cause)
}

internal enum class ProfileWriteFailureKind {
    USERNAME_TAKEN,
    RESERVED_USERNAME,
    PROFILE_ALREADY_EXISTS,
    INVALID_PROFILE,
    OTHER,
}

internal fun classifyProfileWriteFailure(
    code: String?,
    message: String?,
    details: String?,
): ProfileWriteFailureKind {
    val combined = listOfNotNull(message, details).joinToString(" ").lowercase()
    return when {
        code == "23505" &&
                ("profiles_username_unique_idx" in combined || "(username)" in combined) ->
            ProfileWriteFailureKind.USERNAME_TAKEN

        code == "23505" ->
            ProfileWriteFailureKind.PROFILE_ALREADY_EXISTS

        code == "23514" && "username is reserved" in combined ->
            ProfileWriteFailureKind.RESERVED_USERNAME

        code == "23514" ->
            ProfileWriteFailureKind.INVALID_PROFILE

        else ->
            ProfileWriteFailureKind.OTHER
    }
}

internal interface ProfileRemoteDataSource {
    suspend fun fetchProfile(userId: String): UserProfile?

    suspend fun createProfile(
        userId: String,
        draft: ProfileDraft,
        avatarPath: String?,
    ): UserProfile

    suspend fun updateProfile(
        userId: String,
        draft: ProfileDraft,
        avatarPath: String?,
    ): UserProfile

    suspend fun deleteProfile(userId: String)

    suspend fun uploadAvatar(path: String, avatar: ProcessedProfileAvatar)

    suspend fun deleteAvatar(path: String)

    fun publicAvatarUrl(path: String): String
}

internal class SupabaseProfileRemoteDataSource(
    private val client: SupabaseClient,
) : ProfileRemoteDataSource {
    private val avatarBucket
        get() = client.storage.from(PROFILE_AVATAR_BUCKET)

    override suspend fun fetchProfile(userId: String): UserProfile? =
        client.from(PROFILE_TABLE)
            .select(columns = PROFILE_COLUMNS) {
                filter {
                    eq("id", userId)
                }
            }
            .decodeSingleOrNull<JsonObject>()
            ?.toUserProfile()

    override suspend fun createProfile(
        userId: String,
        draft: ProfileDraft,
        avatarPath: String?,
    ): UserProfile = executeProfileWrite {
        client.from(PROFILE_TABLE)
            .insert(
                profilePayload(
                    userId = userId,
                    draft = draft,
                    avatarPath = avatarPath,
                    includeId = true,
                ),
            ) {
                select(PROFILE_COLUMNS)
            }
            .decodeSingle<JsonObject>()
            .toUserProfile()
    }

    override suspend fun updateProfile(
        userId: String,
        draft: ProfileDraft,
        avatarPath: String?,
    ): UserProfile = executeProfileWrite {
        client.from(PROFILE_TABLE)
            .update(
                profilePayload(
                    userId = userId,
                    draft = draft,
                    avatarPath = avatarPath,
                    includeId = false,
                ),
            ) {
                select(PROFILE_COLUMNS)
                filter {
                    eq("id", userId)
                }
            }
            .decodeSingle<JsonObject>()
            .toUserProfile()
    }

    override suspend fun deleteProfile(userId: String) {
        client.from(PROFILE_TABLE).delete {
            filter {
                eq("id", userId)
            }
        }
    }

    override suspend fun uploadAvatar(
        path: String,
        avatar: ProcessedProfileAvatar,
    ) {
        avatarBucket.upload(path, avatar.bytes) {
            upsert = false
            contentType = ContentType.parse(avatar.mimeType)
        }
    }

    override suspend fun deleteAvatar(path: String) {
        avatarBucket.delete(path)
    }

    override fun publicAvatarUrl(path: String): String =
        avatarBucket.publicUrl(path)

    private suspend fun <T> executeProfileWrite(
        block: suspend () -> T,
    ): T = try {
        block()
    } catch (error: PostgrestRestException) {
        throw when (
            classifyProfileWriteFailure(
                code = error.code,
                message = error.message,
                details = error.details?.toString(),
            )
        ) {
            ProfileWriteFailureKind.USERNAME_TAKEN ->
                ProfileRepositoryException.UsernameTaken(error)

            ProfileWriteFailureKind.RESERVED_USERNAME ->
                ProfileRepositoryException.ReservedUsername(error)

            ProfileWriteFailureKind.PROFILE_ALREADY_EXISTS ->
                ProfileRepositoryException.ProfileAlreadyExists(error)

            ProfileWriteFailureKind.INVALID_PROFILE ->
                ProfileRepositoryException.InvalidProfile(error)

            ProfileWriteFailureKind.OTHER -> error
        }
    }
}

internal interface ProfileDataRepository {
    suspend fun loadCached(userId: String): CachedProfileState

    suspend fun refresh(userId: String): UserProfile?

    suspend fun createProfile(
        userId: String,
        draft: ProfileDraft,
        avatarChange: ProfileAvatarChange,
    ): UserProfile

    suspend fun updateProfile(
        profile: UserProfile,
        draft: ProfileDraft,
        avatarChange: ProfileAvatarChange,
    ): UserProfile

    suspend fun deleteProfile(profile: UserProfile)

    fun avatarUrl(path: String?): String?
}

internal class ProfileRepository(
    private val remote: ProfileRemoteDataSource,
    private val cache: ProfileCacheStore,
) : ProfileDataRepository {
    override suspend fun loadCached(userId: String): CachedProfileState =
        cache.load(userId)

    override suspend fun refresh(userId: String): UserProfile? {
        val profile = remote.fetchProfile(userId)
        runCatching {
            if (profile == null) {
                cache.saveNoProfile(userId)
            } else {
                cache.saveProfile(userId, profile)
            }
        }
        return profile
    }

    override suspend fun createProfile(
        userId: String,
        draft: ProfileDraft,
        avatarChange: ProfileAvatarChange,
    ): UserProfile {
        val normalizedDraft = normalizedProfileDraft(draft)
        val replacement = avatarChange as? ProfileAvatarChange.Replace
        val candidatePath = replacement?.let {
            newProfileAvatarPath(userId, it.avatar.fileExtension)
        }

        val profile = try {
            if (replacement != null && candidatePath != null) {
                remote.uploadAvatar(candidatePath, replacement.avatar)
            }
            remote.createProfile(
                userId = userId,
                draft = normalizedDraft,
                avatarPath = candidatePath,
            )
        } catch (error: Throwable) {
            candidatePath?.let { path ->
                runCatching { remote.deleteAvatar(path) }
            }
            throw error
        }

        runCatching { cache.saveProfile(userId, profile) }
        return profile
    }

    override suspend fun updateProfile(
        profile: UserProfile,
        draft: ProfileDraft,
        avatarChange: ProfileAvatarChange,
    ): UserProfile {
        val normalizedDraft = normalizedProfileDraft(draft)
        val replacement = avatarChange as? ProfileAvatarChange.Replace
        val candidatePath = replacement?.let {
            newProfileAvatarPath(profile.id, it.avatar.fileExtension)
        }
        val nextAvatarPath = when (avatarChange) {
            ProfileAvatarChange.Unchanged -> profile.avatarPath
            ProfileAvatarChange.Remove -> null
            is ProfileAvatarChange.Replace -> candidatePath
        }

        val updatedProfile = try {
            if (replacement != null && candidatePath != null) {
                remote.uploadAvatar(candidatePath, replacement.avatar)
            }
            remote.updateProfile(
                userId = profile.id,
                draft = normalizedDraft,
                avatarPath = nextAvatarPath,
            )
        } catch (error: Throwable) {
            candidatePath?.let { path ->
                runCatching { remote.deleteAvatar(path) }
            }
            throw error
        }

        runCatching { cache.saveProfile(profile.id, updatedProfile) }

        val previousAvatarPath = profile.avatarPath
        if (
            previousAvatarPath != null &&
            previousAvatarPath != updatedProfile.avatarPath
        ) {
            runCatching { remote.deleteAvatar(previousAvatarPath) }
        }
        return updatedProfile
    }

    override suspend fun deleteProfile(profile: UserProfile) {
        remote.deleteProfile(profile.id)
        runCatching { cache.saveNoProfile(profile.id) }
        profile.avatarPath?.let { path ->
            runCatching { remote.deleteAvatar(path) }
        }
    }

    override fun avatarUrl(path: String?): String? =
        path?.trim()?.takeIf { it.isNotEmpty() }?.let(remote::publicAvatarUrl)
}

internal fun newProfileAvatarPath(
    userId: String,
    fileExtension: String,
): String {
    val normalizedUserId = userId.trim()
    require(normalizedUserId.isNotEmpty()) { "userId is required" }
    val normalizedExtension = fileExtension.trim().lowercase().trimStart('.')
    require(normalizedExtension.isNotEmpty()) { "fileExtension is required" }
    return "$normalizedUserId/${UUID.randomUUID()}.$normalizedExtension"
}

private fun profilePayload(
    userId: String,
    draft: ProfileDraft,
    avatarPath: String?,
    includeId: Boolean,
): JsonObject = buildJsonObject {
    if (includeId) {
        put("id", JsonPrimitive(userId))
    }
    put("username", JsonPrimitive(draft.username))
    put(
        "display_name",
        draft.displayName.profileNullIfBlank()?.let { JsonPrimitive(it) } ?: JsonNull,
    )
    put(
        "avatar_path",
        avatarPath?.let { JsonPrimitive(it) } ?: JsonNull,
    )
    put(
        "bio",
        draft.bio.profileNullIfBlank()?.let { JsonPrimitive(it) } ?: JsonNull,
    )
    put(
        "website_url",
        draft.websiteUrl.profileNullIfBlank()?.let { JsonPrimitive(it) } ?: JsonNull,
    )
}

private fun JsonObject.toUserProfile(): UserProfile = UserProfile(
    id = requiredString("id"),
    username = requiredString("username"),
    displayName = optionalString("display_name"),
    avatarPath = optionalString("avatar_path"),
    bio = optionalString("bio"),
    websiteUrl = optionalString("website_url"),
)

private fun JsonObject.requiredString(key: String): String =
    optionalString(key) ?: error("Missing profile field: $key")

private fun JsonObject.optionalString(key: String): String? =
    get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
