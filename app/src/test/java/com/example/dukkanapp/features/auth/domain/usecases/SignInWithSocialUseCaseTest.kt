package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SignInWithSocialUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val syncSignedInUser = mockk<SyncSignedInUserUseCase>()
    private val useCase =
        SignInWithSocialUseCase(authRepository, sessionRepository, syncSignedInUser)
    private val credential = SocialCredential.Google("id_token")
    private val googleUser =
        testAuthUser(isEmailVerified = true, providerIds = listOf(AuthProvider.GOOGLE))

    @Before
    fun setUp() {
        coEvery {
            sessionRepository.setRememberMe(any())
        } just Runs
        coEvery {
            syncSignedInUser(
                SyncSignedInUserUseCaseParams(
                    any(), any()
                )
            )
        } returns AppResult.Success(Unit)
    }

    @Test
    fun `on success saves keep me logged in and sync the profile`() = runTest {
        // arrange
        val outCome = SignInOutcome(googleUser, isNewUser = true)
        coEvery { authRepository.signInWithSocial(credential) } returns AppResult.Success(outCome)
        // act
        val result = useCase(SignInWithSocialUseCaseParams(credential, rememberMe = false))
        // assert
        assertEquals(AppResult.Success(outCome), result)
        coVerify { sessionRepository.setRememberMe(false) }
        coVerify { syncSignedInUser(SyncSignedInUserUseCaseParams(googleUser, null)) }
    }

    @Test
    fun `on failure changes nothing`() = runTest {
        coEvery { authRepository.signInWithSocial(any()) } returns
                AppResult.Failure(AppFailure.Auth.AccountExistsWithDifferentCredential)

        val result = useCase(SignInWithSocialUseCaseParams(credential, rememberMe = false))

        assertEquals(
            AppResult.Failure(AppFailure.Auth.AccountExistsWithDifferentCredential),
            result
        )
        coVerify(exactly = 0) { sessionRepository.setRememberMe(any()) }
        coVerify(exactly = 0) { syncSignedInUser(SyncSignedInUserUseCaseParams(any(), any())) }
    }
}