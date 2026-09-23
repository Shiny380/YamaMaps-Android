package com.dmcdev.yama.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileCacheStoreTest {
    @Test
    fun encodeDecode_preservesProfileAndNoProfileStates() {
        val profile = UserProfile(
            id = "user-1",
            username = "dan",
            displayName = "Dan",
            avatarPath = "user-1/avatar.webp",
            bio = "Bio",
            websiteUrl = "example.com",
        )
        val encoded = DataStoreProfileCacheStore.encodeSnapshots(
            mapOf(
                "user-1" to CachedProfileState.Profile(profile),
                "user-2" to CachedProfileState.NoProfile,
                "user-3" to CachedProfileState.Unknown,
            ),
        )

        val decoded = DataStoreProfileCacheStore.decodeSnapshots(encoded)

        assertEquals(CachedProfileState.Profile(profile), decoded["user-1"])
        assertEquals(CachedProfileState.NoProfile, decoded["user-2"])
        assertTrue("user-3" !in decoded)
    }

    @Test
    fun decodeMalformedCache_returnsEmptyMap() {
        assertTrue(
            DataStoreProfileCacheStore.decodeSnapshots("{not-json").isEmpty(),
        )
    }
}
