package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.features.auth.data.datasources.remote.UserRemoteDataSource
import com.example.dukkanapp.features.auth.data.mapper.UserFields
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.testutil.FakeErrorReporter
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class UserRepositoryImplTest {
    private val remote = mockk<UserRemoteDataSource>()
    private val repository = UserRepositoryImpl(remote, DefaultFailureMapper(FakeErrorReporter()))

    @Test
    fun `builds the document from the sign-up form`() = runTest {
        val newDocument = slot<Map<String, Any?>>()
        coEvery {
            remote.createOrUpdate("uid-1", capture(newDocument), any())
        } just Runs
        val result = repository.createOrSyncProfile(
            user = testAuthUser(),
            languageCode = "fr",
            newProfile = NewUserProfile("Amira", "Ben Salah", marketingOptIn = true)
        )

        assertEquals(AppResult.Success(Unit), result)
        assertEquals("Amira", newDocument.captured[UserFields.FIRST_NAME])
        assertEquals(true, newDocument.captured[UserFields.MARKETING_NOTIFICATIONS_ENABLED])
    }

    @Test
    fun `takes the names from the display name when there is no form`() = runTest {
        val newDocument = slot<Map<String, Any?>>()
        coEvery { remote.createOrUpdate(any(), capture(newDocument), any()) } just Runs

        repository.createOrSyncProfile(
            testAuthUser(displayName = "Sami Trabelsi"),
            "fr",
            newProfile = null
        )

        assertEquals("Sami", newDocument.captured[UserFields.FIRST_NAME])
        assertEquals("Trabelsi", newDocument.captured[UserFields.LAST_NAME])
        assertEquals(false, newDocument.captured[UserFields.MARKETING_NOTIFICATIONS_ENABLED])
    }

    @Test
    fun `returns PermissionDenied when the rules refuse the write`() = runTest {
        coEvery {
            remote.createOrUpdate(any(), any(), any())
        } throws AppException.Firestore.PermissionDenied()
        val result = repository.createOrSyncProfile(testAuthUser(), "fr", newProfile = null)
    }
}