package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncSignedInUserUseCaseTest {
    private val userRepo = mockk<UserRepository>()
    private val languageRepo = mockk<LanguageRepository>()
    private val useCase = SyncSignedInUserUseCase(userRepo, languageRepo)
    private val user = testAuthUser()

    @Before
    fun setUp() {
        every { languageRepo.selectedLanguageCode } returns flowOf("fr")
    }

    @Test
    fun `write the profile in app language`() = runTest {
        // arrange
        val profile = NewUserProfile("Amira", "Ben Salah", marketingOptIn = true)
        coEvery {
            userRepo.createOrSyncProfile(any(), any(), any())
        } returns AppResult.Success(Unit)
        // act
        val result = useCase(SyncSignedInUserUseCaseParams(user, profile))
        // assert: called exactly once, with these exact arguments
        coVerify(exactly = 1) { userRepo.createOrSyncProfile(user, "fr", profile) }
        assertEquals(AppResult.Success(Unit), result)
    }

    @Test
    fun `returns the failure when the profile write fails`() = runTest {
        coEvery { userRepo.createOrSyncProfile(any(), any(), any()) } returns
                AppResult.Failure(AppFailure.Data.PermissionDenied)

        // Nothing is thrown: the failure comes back as a value.
        val result = useCase(SyncSignedInUserUseCaseParams(user))

        assertEquals(AppResult.Failure(AppFailure.Data.PermissionDenied), result)
    }

    @Test
    fun `gives up waiting after 5 seconds`() = runTest {
        // A write that never finishes, like Firestore offline.
        coEvery {
            userRepo.createOrSyncProfile(any(), any(), any())
        } coAnswers { awaitCancellation() }

        val result = useCase(SyncSignedInUserUseCaseParams(user))

        // Virtual time: runTest skips the 5 s instantly, but the clock still says 5000.
        assertEquals(5_000L, currentTime)
        assertEquals(AppResult.Failure(AppFailure.Network.ServiceUnavailable), result)
    }
}
