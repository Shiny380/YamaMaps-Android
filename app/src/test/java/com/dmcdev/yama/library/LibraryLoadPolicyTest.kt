package com.dmcdev.yama.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLoadPolicyTest {

    @Test
    fun shouldBootstrapLibraryFromRemote_returnsTrueForFirstAuthenticatedUserLoad() {
        assertTrue(
            shouldBootstrapLibraryFromRemote(
                userId = "user-1",
                attemptedUserIds = emptySet(),
            ),
        )
    }

    @Test
    fun shouldBootstrapLibraryFromRemote_returnsFalseAfterUserBootstrap() {
        assertFalse(
            shouldBootstrapLibraryFromRemote(
                userId = "user-1",
                attemptedUserIds = setOf("user-1"),
            ),
        )
    }

    @Test
    fun shouldBootstrapLibraryFromRemote_returnsTrueForDifferentUser() {
        assertTrue(
            shouldBootstrapLibraryFromRemote(
                userId = "user-2",
                attemptedUserIds = setOf("user-1"),
            ),
        )
    }

    @Test
    fun didLibraryContentChangeDuringLoad_returnsTrueWhenEitherRepositoryChanges() {
        assertTrue(
            didLibraryContentChangeDuringLoad(
                canvasTokenBeforeLoad = 4L,
                canvasTokenAfterLoad = 5L,
                routeTokenBeforeLoad = 8L,
                routeTokenAfterLoad = 8L,
            ),
        )
        assertTrue(
            didLibraryContentChangeDuringLoad(
                canvasTokenBeforeLoad = 4L,
                canvasTokenAfterLoad = 4L,
                routeTokenBeforeLoad = 8L,
                routeTokenAfterLoad = 9L,
            ),
        )
        assertFalse(
            didLibraryContentChangeDuringLoad(
                canvasTokenBeforeLoad = 4L,
                canvasTokenAfterLoad = 4L,
                routeTokenBeforeLoad = 8L,
                routeTokenAfterLoad = 8L,
            ),
        )
    }

    @Test
    fun shouldBootstrapLibraryFromRemote_returnsFalseWhenUserIdMissing() {
        assertFalse(
            shouldBootstrapLibraryFromRemote(
                userId = null,
                attemptedUserIds = emptySet(),
            ),
        )
        assertFalse(
            shouldBootstrapLibraryFromRemote(
                userId = " ",
                attemptedUserIds = emptySet(),
            ),
        )
    }
}
