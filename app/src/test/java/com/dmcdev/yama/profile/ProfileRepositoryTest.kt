package com.dmcdev.yama.profile

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class ProfileRepositoryTest {
    @Test
    fun updateProfile_replacesAvatarAndDeletesPreviousObject() = runBlocking {
        val remote = FakeProfileRemoteDataSource()
        val cache = FakeProfileCacheStore()
        val repository = ProfileRepository(remote, cache)
        val existing = testProfile(avatarPath = "user-1/old.webp")
        val replacement = testAvatar()

        val updated = repository.updateProfile(
            profile = existing,
            draft = existing.toDraft().copy(displayName = "Updated"),
            avatarChange = ProfileAvatarChange.Replace(replacement),
        )

        assertEquals("Updated", updated.displayName)
        assertEquals(1, remote.uploadedPaths.size)
        assertEquals(remote.uploadedPaths.single(), updated.avatarPath)
        assertTrue(updated.avatarPath!!.startsWith("user-1/"))
        assertTrue(updated.avatarPath!!.endsWith(".webp"))
        assertEquals(listOf("user-1/old.webp"), remote.deletedPaths)
        assertEquals(CachedProfileState.Profile(updated), cache.state)
    }

    @Test
    fun updateProfile_failedDatabaseWriteDeletesCandidateButKeepsOldAvatar() = runBlocking {
        val remote = FakeProfileRemoteDataSource().apply {
            updateError = IOException("db failed")
        }
        val cache = FakeProfileCacheStore()
        val repository = ProfileRepository(remote, cache)
        val existing = testProfile(avatarPath = "user-1/old.webp")

        try {
            repository.updateProfile(
                profile = existing,
                draft = existing.toDraft(),
                avatarChange = ProfileAvatarChange.Replace(testAvatar()),
            )
            fail("Expected update failure")
        } catch (_: IOException) {
            // Expected.
        }

        assertEquals(1, remote.uploadedPaths.size)
        assertEquals(remote.uploadedPaths.single(), remote.deletedPaths.single())
        assertTrue("user-1/old.webp" !in remote.deletedPaths)
        assertNull(cache.state)
    }

    @Test
    fun updateProfile_removeAvatarClearsPointerThenDeletesObject() = runBlocking {
        val remote = FakeProfileRemoteDataSource()
        val cache = FakeProfileCacheStore()
        val repository = ProfileRepository(remote, cache)
        val existing = testProfile(avatarPath = "user-1/old.webp")

        val updated = repository.updateProfile(
            profile = existing,
            draft = existing.toDraft(),
            avatarChange = ProfileAvatarChange.Remove,
        )

        assertNull(updated.avatarPath)
        assertEquals(listOf("user-1/old.webp"), remote.deletedPaths)
    }

    @Test
    fun createProfile_failedWriteCleansUploadedCandidate() = runBlocking {
        val remote = FakeProfileRemoteDataSource().apply {
            createError = IOException("insert failed")
        }
        val repository = ProfileRepository(remote, FakeProfileCacheStore())

        try {
            repository.createProfile(
                userId = "user-1",
                draft = ProfileDraft(username = "dan"),
                avatarChange = ProfileAvatarChange.Replace(testAvatar()),
            )
            fail("Expected create failure")
        } catch (_: IOException) {
            // Expected.
        }

        assertEquals(remote.uploadedPaths.single(), remote.deletedPaths.single())
    }

    @Test
    fun deleteProfile_cachesNoProfileAndDeletesReferencedAvatar() = runBlocking {
        val remote = FakeProfileRemoteDataSource()
        val cache = FakeProfileCacheStore()
        val repository = ProfileRepository(remote, cache)
        val profile = testProfile(avatarPath = "user-1/avatar.webp")

        repository.deleteProfile(profile)

        assertEquals(listOf("user-1"), remote.deletedProfileIds)
        assertEquals(listOf("user-1/avatar.webp"), remote.deletedPaths)
        assertEquals(CachedProfileState.NoProfile, cache.state)
    }

    @Test
    fun classifyWriteFailure_mapsUsernameConstraints() {
        assertEquals(
            ProfileWriteFailureKind.USERNAME_TAKEN,
            classifyProfileWriteFailure(
                code = "23505",
                message = "duplicate key value violates unique constraint profiles_username_unique_idx",
                details = "Key (username)=(dan) already exists.",
            ),
        )
        assertEquals(
            ProfileWriteFailureKind.RESERVED_USERNAME,
            classifyProfileWriteFailure(
                code = "23514",
                message = "username is reserved",
                details = null,
            ),
        )
    }

    private fun testProfile(
        avatarPath: String?,
    ): UserProfile = UserProfile(
        id = "user-1",
        username = "dan",
        displayName = "Dan",
        avatarPath = avatarPath,
        bio = null,
        websiteUrl = null,
    )

    private fun testAvatar(): ProcessedProfileAvatar = ProcessedProfileAvatar(
        bytes = byteArrayOf(1, 2, 3),
        mimeType = "image/webp",
        fileExtension = "webp",
        previewUri = "content://avatar",
    )
}

private class FakeProfileCacheStore : ProfileCacheStore {
    var state: CachedProfileState? = null

    override suspend fun load(userId: String): CachedProfileState =
        state ?: CachedProfileState.Unknown

    override suspend fun saveProfile(
        userId: String,
        profile: UserProfile,
    ) {
        state = CachedProfileState.Profile(profile)
    }

    override suspend fun saveNoProfile(userId: String) {
        state = CachedProfileState.NoProfile
    }
}

private class FakeProfileRemoteDataSource : ProfileRemoteDataSource {
    val uploadedPaths = mutableListOf<String>()
    val deletedPaths = mutableListOf<String>()
    val deletedProfileIds = mutableListOf<String>()
    var createError: Throwable? = null
    var updateError: Throwable? = null

    override suspend fun fetchProfile(userId: String): UserProfile? = null

    override suspend fun createProfile(
        userId: String,
        draft: ProfileDraft,
        avatarPath: String?,
    ): UserProfile {
        createError?.let { throw it }
        return UserProfile(
            id = userId,
            username = draft.username,
            displayName = draft.displayName.profileNullIfBlank(),
            avatarPath = avatarPath,
            bio = draft.bio.profileNullIfBlank(),
            websiteUrl = draft.websiteUrl.profileNullIfBlank(),
        )
    }

    override suspend fun updateProfile(
        userId: String,
        draft: ProfileDraft,
        avatarPath: String?,
    ): UserProfile {
        updateError?.let { throw it }
        return UserProfile(
            id = userId,
            username = draft.username,
            displayName = draft.displayName.profileNullIfBlank(),
            avatarPath = avatarPath,
            bio = draft.bio.profileNullIfBlank(),
            websiteUrl = draft.websiteUrl.profileNullIfBlank(),
        )
    }

    override suspend fun deleteProfile(userId: String) {
        deletedProfileIds += userId
    }

    override suspend fun uploadAvatar(
        path: String,
        avatar: ProcessedProfileAvatar,
    ) {
        uploadedPaths += path
    }

    override suspend fun deleteAvatar(path: String) {
        deletedPaths += path
    }

    override fun publicAvatarUrl(path: String): String =
        "https://example.test/storage/$path"
}
